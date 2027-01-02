package nl.mpcjanssen.simpletask;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import android.widget.CompoundButton;

public class FilterOtherFragment extends Fragment {
    final static String TAG = FilterOtherFragment.class.getSimpleName();

    private CheckBox cbHideCompleted;
    private CheckBox cbHideFuture;
    private CheckBox cbHideHidden;
    private CheckBox cbCreateAsThreshold;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Log.d(TAG, "onCreate() this:" + this);
    }

    @Override
    public void onDestroy() {
        // TODO Auto-generated method stub
        super.onDestroy();
        Log.d(TAG, "onDestroy() this:" + this);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);

        Log.d(TAG, "onSaveInstanceState() this:" + this);
        outState.putBoolean(Query.INTENT_HIDE_COMPLETED_FILTER, getHideCompleted());
        outState.putBoolean(Query.INTENT_HIDE_FUTURE_FILTER, getHideFuture());
        outState.putBoolean(Query.INTENT_HIDE_HIDDEN_FILTER, getHideHidden());
        outState.putBoolean(Query.INTENT_CREATE_AS_THRESHOLD, getCreateAsThreshold());
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, @Nullable Bundle savedInstanceState) {
        Log.d(TAG, "onCreateView() this:" + this + " savedInstance:" + savedInstanceState);

        Bundle arguments = getArguments();

        Log.d(TAG, "Fragment bundle:" + this + " arguments:" + arguments);
        LinearLayout layout = (LinearLayout) inflater.inflate(R.layout.other_filter, container, false);

        cbHideCompleted = layout.findViewById(R.id.cb_show_completed);
        cbHideFuture = layout.findViewById(R.id.cb_show_future);
        cbHideHidden = layout.findViewById(R.id.cb_show_hidden);
        cbCreateAsThreshold = layout.findViewById(R.id.cb_create_is_threshold);
        if (savedInstanceState != null) {
            cbHideCompleted.setChecked(!savedInstanceState.getBoolean(Query.INTENT_HIDE_COMPLETED_FILTER, false));
            cbHideFuture.setChecked(!savedInstanceState.getBoolean(Query.INTENT_HIDE_FUTURE_FILTER, false));
            cbHideHidden.setChecked(!savedInstanceState.getBoolean(Query.INTENT_HIDE_HIDDEN_FILTER, true));
            cbCreateAsThreshold.setChecked(savedInstanceState.getBoolean(Query.INTENT_CREATE_AS_THRESHOLD, false));
        } else {
            cbHideCompleted.setChecked(!arguments.getBoolean(Query.INTENT_HIDE_COMPLETED_FILTER, false));
            cbHideFuture.setChecked(!arguments.getBoolean(Query.INTENT_HIDE_FUTURE_FILTER, false));
            cbHideHidden.setChecked(!arguments.getBoolean(Query.INTENT_HIDE_HIDDEN_FILTER, true));
            cbCreateAsThreshold.setChecked(arguments.getBoolean(Query.INTENT_CREATE_AS_THRESHOLD, false));
        }

        CompoundButton.OnCheckedChangeListener listener = (buttonView, isChecked) -> syncToViewModel();
        cbHideCompleted.setOnCheckedChangeListener(listener);
        cbHideFuture.setOnCheckedChangeListener(listener);
        cbHideHidden.setOnCheckedChangeListener(listener);
        cbCreateAsThreshold.setOnCheckedChangeListener(listener);

        return layout;
    }

    @Override
    public void onDestroyView() {
        syncToViewModel();
        super.onDestroyView();
    }

    private void syncToViewModel() {
        if (!isAdded() || getActivity() == null || cbHideCompleted == null) return;
        FilterViewModel vm = new ViewModelProvider(requireActivity()).get(FilterViewModel.class);
        vm.updateOther(
            getHideCompleted(),
            getHideFuture(),
            getHideHidden(),
            getCreateAsThreshold()
        );
    }

    public boolean getHideCompleted() {
        Bundle arguments = getArguments();
        if (cbHideCompleted == null) {
            return arguments.getBoolean(Query.INTENT_HIDE_COMPLETED_FILTER, false);
        } else {
            return !cbHideCompleted.isChecked();
        }
    }

    public boolean getHideFuture() {
        Bundle arguments = getArguments();
        if (cbHideFuture == null) {
            return arguments.getBoolean(Query.INTENT_HIDE_FUTURE_FILTER, false);
        } else {
            return !cbHideFuture.isChecked();
        }
    }

    public boolean getHideHidden() {
        Bundle arguments = getArguments();
        if (cbHideHidden == null) {
            return arguments.getBoolean(Query.INTENT_HIDE_HIDDEN_FILTER, true);
        } else {
            return !cbHideHidden.isChecked();
        }
    }

    public boolean getCreateAsThreshold() {
        Bundle arguments = getArguments();
        if (cbCreateAsThreshold == null) {
            return arguments.getBoolean(Query.INTENT_CREATE_AS_THRESHOLD, false);
        } else {
            return cbCreateAsThreshold.isChecked();
        }
    }
}